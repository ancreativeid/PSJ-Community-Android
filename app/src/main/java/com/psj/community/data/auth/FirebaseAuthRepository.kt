package com.psj.community.data.auth

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.UserAccount
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class FirebaseAuthRepository {

    private companion object {
        const val ADMIN_PSJ_UID = "UeCyjzZDMfee8abpngslBfnwRev2"
    }

    private val auth = FirebaseAuth.getInstance()

    private val database =
        FirebaseDatabase.getInstance().reference

    suspend fun login(
        email: String,
        password: String
    ): Result<UserAccount> {

        return try {
            val result = auth.signInWithEmailAndPassword(
                email.trim(),
                password
            ).await()

            val uid = result.user?.uid
                ?: throw Exception("UID akun tidak ditemukan")

            val snapshot = database
                .child("accounts")
                .child(uid)
                .get()
                .await()

            if (!snapshot.exists()) {
                auth.signOut()
                throw Exception("Data akun belum terdaftar di PSJ.")
            }

            val account =
                snapshot.getValue(UserAccount::class.java)
                    ?: throw Exception("Data profil akun tidak valid.")

            if (!account.status.equals("active", ignoreCase = true) ||
                !account.role.equals("super_admin", ignoreCase = true)
            ) {
                auth.signOut()
                throw Exception("Login email hanya untuk Super Admin. Admin masuk menggunakan ID anggota dan password.")
            }

            Result.success(account)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }


    suspend fun loginMember(
        memberId: String,
        password: String
    ): Result<UserAccount> {
        return try {
            val responseText = withContext(Dispatchers.IO) {
                val connection = URL(
                    "https://psj-community-api-v2.ancreative-id.workers.dev"
                ).openConnection() as HttpURLConnection

                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 20000
                    connection.readTimeout = 30000
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")

                    val body = JSONObject().apply {
                        put("action", "memberLogin")
                        put("memberId", memberId.trim().uppercase())
                        put("password", password)
                    }

                    connection.outputStream.use {
                        it.write(body.toString().toByteArray(Charsets.UTF_8))
                    }

                    val status = connection.responseCode
                    val stream = if (status in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }
                    val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (status !in 200..299) {
                        val message = try {
                            JSONObject(text).optString("message", "Login anggota gagal.")
                        } catch (_: Exception) {
                            "Login anggota gagal."
                        }
                        throw Exception(message)
                    }
                    text
                } finally {
                    connection.disconnect()
                }
            }

            val payload = JSONObject(responseText)
            if (!payload.optBoolean("success", false)) {
                throw Exception(payload.optString("message", "Login anggota gagal."))
            }

            val customToken = payload.optString("customToken")
            if (customToken.isBlank()) {
                throw Exception("Token login tidak diterima dari server.")
            }

            val authResult = auth.signInWithCustomToken(customToken).await()
            val uid = authResult.user?.uid
                ?: throw Exception("UID akun tidak ditemukan.")

            val snapshot = database.child("accounts").child(uid).get().await()
            if (!snapshot.exists()) {
                auth.signOut()
                throw Exception("Data akun belum terdaftar di PSJ.")
            }

            val account = snapshot.getValue(UserAccount::class.java)
                ?: throw Exception("Data profil akun tidak valid.")

            val normalizedId = memberId.trim().uppercase()
            val normalizedRole = account.role.trim().lowercase()
            val normalizedStatus = account.status.trim().lowercase()

            // Akun Admin PSJ-006 adalah akun terpisah dari akun Super Admin.
            // Login Admin PSJ-006 tetap melalui ID + password, dengan UID Admin
            // yang sudah ditetapkan; sesi ini tidak dinaikkan menjadi Super Admin.
            val isPsj006Admin =
                normalizedId == "PSJ-006" &&
                uid == ADMIN_PSJ_UID &&
                normalizedRole == "admin"

            val isRegularMemberOrAdmin =
                normalizedRole in setOf("member", "admin") &&
                account.memberId.trim().uppercase() == normalizedId

            val isActive = normalizedStatus in setOf("active", "aktif")

            if (!isActive || !(isPsj006Admin || isRegularMemberOrAdmin)) {
                auth.signOut()
                throw Exception(
                    when {
                        !isActive -> "Akun tidak aktif. Hubungi Super Admin PSJ."
                        normalizedId == "PSJ-006" && uid != ADMIN_PSJ_UID ->
                            "Akun PSJ-006 tidak cocok dengan akun Admin PSJ."
                        else -> "Role akun atau ID anggota tidak sesuai."
                    }
                )
            }

            Result.success(account)
        } catch (e: Exception) {
            auth.signOut()
            Result.failure(e)
        }
    }

    suspend fun requestMemberPasswordReset(memberId: String): Result<Boolean> {
        return try {
            val responseText = withContext(Dispatchers.IO) {
                val connection = URL(
                    "https://psj-community-api-v2.ancreative-id.workers.dev"
                ).openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 20000
                    connection.readTimeout = 30000
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    val body = JSONObject().apply {
                        put("action", "memberPasswordReset")
                        put("memberId", memberId.trim().uppercase())
                    }
                    connection.outputStream.use {
                        it.write(body.toString().toByteArray(Charsets.UTF_8))
                    }
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (status !in 200..299) {
                        val message = try {
                            JSONObject(text).optString("message", "Permintaan reset password gagal.")
                        } catch (_: Exception) {
                            "Permintaan reset password gagal."
                        }
                        throw Exception(message)
                    }
                    text
                } finally {
                    connection.disconnect()
                }
            }
            val payload = JSONObject(responseText)
            if (!payload.optBoolean("success", false)) {
                throw Exception(payload.optString("message", "Permintaan reset password gagal."))
            }
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun logout() {
        auth.signOut()
    }

    fun currentUid(): String? {
        return auth.currentUser?.uid
    }
}
