@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.psj.community.data.model.UserAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.URL
import java.net.HttpURLConnection
import org.json.JSONObject

private const val APPROVAL_DATABASE =
    "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"

private data class ProfileApprovalItem(
    val memberId: String,
    val requestId: String,
    val requestedBy: String,
    val requestedAt: String,
    val changes: Map<String, String>,
    val oldPhotoUrl: String
)

@Composable
fun ProfileApprovalScreen(
    account: UserAccount,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()

    var requests by remember {
        mutableStateOf<List<ProfileApprovalItem>>(emptyList())
    }

    var loading by remember { mutableStateOf(true) }
    var processing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    // Pemulihan akun anggota lama yang belum memiliki UID / accounts/{uid}.
    var showAccountSyncDialog by remember { mutableStateOf(false) }
    var syncMemberId by remember { mutableStateOf("") }
    var syncEmail by remember { mutableStateOf("") }
    var syncMemberName by remember { mutableStateOf("") }
    var syncLoading by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf("") }

    var privacyMigrationLoading by remember { mutableStateOf(false) }
    var privacyMigrationMessage by remember { mutableStateOf("") }
    var privacyMigrationFields by remember { mutableStateOf(0) }
    var privacyMigrationMembers by remember { mutableStateOf(0) }
    var showPrivacyMigrationConfirm by remember { mutableStateOf(false) }

    val database = remember {
        FirebaseDatabase.getInstance(APPROVAL_DATABASE).reference
    }

    suspend fun loadRequests() {
        loading = true

        try {
            val snapshot = database
                .child("profileChanges")
                .get()
                .await()

            val result = mutableListOf<ProfileApprovalItem>()

            for (memberNode in snapshot.children) {
                val memberId = memberNode.key ?: continue

                for (requestNode in memberNode.children) {
                    val requestId = requestNode.key ?: continue

                    val status = requestNode
                        .child("status")
                        .getValue(String::class.java)

                    if (status != "pending") continue

                    val changes = requestNode
                        .child("changes")
                        .children
                        .associate { child ->
                            child.key.orEmpty() to
                                (child.getValue(String::class.java) ?: "")
                        }

                    val oldPhotoUrl = database
                        .child("members")
                        .child("active")
                        .child(memberId)
                        .child("photoUrl")
                        .get()
                        .await()
                        .getValue(String::class.java)
                        .orEmpty()

                    result.add(
                        ProfileApprovalItem(
                            memberId = memberId,
                            requestId = requestId,
                            requestedBy = requestNode
                                .child("requestedBy")
                                .getValue(String::class.java).orEmpty(),
                            requestedAt = requestNode
                                .child("requestedAt")
                                .value?.toString().orEmpty(),
                            changes = changes,
                            oldPhotoUrl = oldPhotoUrl
                        )
                    )
                }
            }

            requests = result

        } catch (e: Exception) {
            message = "Gagal memuat pengajuan: ${e.message}"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(account.role) {
        if (account.role == "super_admin") {
            loadRequests()
        } else {
            loading = false
        }
    }

    fun reviewRequest(
        item: ProfileApprovalItem,
        approved: Boolean
    ) {
        if (account.role != "super_admin" || processing) return

        scope.launch {
            processing = true
            message = ""

            try {
                val uid = com.google.firebase.auth.FirebaseAuth
                    .getInstance()
                    .currentUser?.uid
                    ?: throw Exception("Sesi login tidak ditemukan.")


                if (approved) {
                    val requestedEmail = item.changes["email"].orEmpty().trim()
                    val privateEmail = database.child("members").child("private").child(item.memberId)
                        .child("email").get().await().getValue(String::class.java).orEmpty().trim()
                    val accountsSnapshot = database.child("accounts").get().await()
                    val accountEmail = accountsSnapshot.children.firstOrNull {
                        it.child("memberId").getValue(String::class.java) == item.memberId
                    }?.child("email")?.getValue(String::class.java).orEmpty().trim()
                    val currentEmail = privateEmail.ifBlank { accountEmail }
                    if (requestedEmail.isNotBlank() && !requestedEmail.equals(currentEmail, ignoreCase = true)) {
                        val currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                            ?: throw Exception("Sesi Super Admin tidak ditemukan.")
                        val idToken = currentUser.getIdToken(false).await().token
                            ?: throw Exception("Token Super Admin tidak tersedia.")
                        val emailResult = withContext(Dispatchers.IO) {
                            val connection = URL("https://psj-community-api-v2.ancreative-id.workers.dev").openConnection() as HttpURLConnection
                            try {
                                connection.requestMethod = "POST"
                                connection.connectTimeout = 20000
                                connection.readTimeout = 30000
                                connection.doOutput = true
                                connection.setRequestProperty("Content-Type", "application/json")
                                connection.setRequestProperty("Authorization", "Bearer $idToken")
                                val body = JSONObject().apply {
                                    put("action", "approveMemberEmailChange")
                                    put("memberId", item.memberId)
                                    put("email", requestedEmail)
                                }
                                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                                val status = connection.responseCode
                                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                                val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                                val result = try { JSONObject(responseText) } catch (_: Exception) {
                                    throw Exception("Respons Cloudflare Worker tidak valid.")
                                }
                                if (status !in 200..299 || !result.optBoolean("success", false)) {
                                    throw Exception(result.optString("message", "Gagal memperbarui email anggota."))
                                }
                                result
                            } finally { connection.disconnect() }
                        }
                    }
                }

                val currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                    ?: throw Exception("Sesi Super Admin tidak ditemukan.")
                val idToken = currentUser.getIdToken(false).await().token
                    ?: throw Exception("Token Super Admin tidak tersedia.")
                withContext(Dispatchers.IO) {
                    val connection = URL("https://psj-community-api-v2.ancreative-id.workers.dev").openConnection() as HttpURLConnection
                    try {
                        connection.requestMethod = "POST"
                        connection.connectTimeout = 20000
                        connection.readTimeout = 60000
                        connection.doOutput = true
                        connection.setRequestProperty("Content-Type", "application/json")
                        connection.setRequestProperty("Authorization", "Bearer $idToken")
                        val body = JSONObject().apply {
                            put("action", "decideProfileChange")
                            put("memberId", item.memberId)
                            put("requestId", item.requestId)
                            put("approved", approved)
                        }
                        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                        val status = connection.responseCode
                        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                        val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                        val result = try { JSONObject(responseText) } catch (_: Exception) {
                            throw Exception("Respons Cloudflare Worker tidak valid.")
                        }
                        if (status !in 200..299 || !result.optBoolean("success", false)) {
                            throw Exception(result.optString("message", "Gagal memproses perubahan profil."))
                        }
                    } finally { connection.disconnect() }
                }


                message = if (approved) {
                    "Pengajuan ${item.memberId} berhasil disetujui."
                } else {
                    "Pengajuan ${item.memberId} ditolak."
                }

                loadRequests()

            } catch (e: Exception) {
                message = "Gagal memproses: ${e.message}"
            } finally {
                processing = false
            }
        }
    }

    suspend fun callPrivacyMigration(dryRun: Boolean): JSONObject {
        val currentUser = com.google.firebase.auth.FirebaseAuth
            .getInstance().currentUser
            ?: throw Exception("Sesi Super Admin tidak ditemukan.")
        val idToken = currentUser.getIdToken(false).await().token
            ?: throw Exception("Token Super Admin tidak tersedia.")
        val responseText = withContext(Dispatchers.IO) {
            val connection = URL(
                "https://psj-community-api-v2.ancreative-id.workers.dev"
            ).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 20000
                connection.readTimeout = 60000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Authorization", "Bearer $idToken")
                val body = JSONObject().apply {
                    put("action", "migrateMemberPrivateData")
                    put("dryRun", dryRun)
                }
                connection.outputStream.use {
                    it.write(body.toString().toByteArray(Charsets.UTF_8))
                }
                val statusCode = connection.responseCode
                val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (statusCode !in 200..299) {
                    val error = try {
                        JSONObject(response).optString("message", "Migrasi data pribadi gagal.")
                    } catch (_: Exception) {
                        "Migrasi data pribadi gagal."
                    }
                    throw Exception(error)
                }
                response
            } finally {
                connection.disconnect()
            }
        }
        val payload = JSONObject(responseText)
        if (!payload.optBoolean("success", false)) {
            throw Exception(payload.optString("message", "Migrasi data pribadi gagal."))
        }
        return payload
    }

    fun checkPrivacyMigration() {
        scope.launch {
            privacyMigrationLoading = true
            privacyMigrationMessage = ""
            try {
                val result = callPrivacyMigration(true)
                privacyMigrationMembers = result.optInt("membersScanned")
                privacyMigrationFields = result.optInt("fieldsToMove") +
                    result.optInt("legacyFieldsToRemove")
                privacyMigrationMessage =
                    "Pemeriksaan selesai: ${privacyMigrationMembers} profil diperiksa, " +
                    "${privacyMigrationFields} item data perlu dipindahkan/dibersihkan. Tidak ada data yang diubah."
                showPrivacyMigrationConfirm = privacyMigrationFields > 0
                if (privacyMigrationFields == 0) {
                    privacyMigrationMessage =
                        "Data pribadi sudah terpisah. Tidak ditemukan data lama yang perlu dipindahkan."
                }
            } catch (e: Exception) {
                privacyMigrationMessage = e.message ?: "Pemeriksaan migrasi gagal."
            } finally {
                privacyMigrationLoading = false
            }
        }
    }

    fun executePrivacyMigration() {
        scope.launch {
            privacyMigrationLoading = true
            privacyMigrationMessage = ""
            try {
                val result = callPrivacyMigration(false)
                val verification = callPrivacyMigration(true)
                val remaining = verification.optInt("fieldsToMove") +
                    verification.optInt("legacyFieldsToRemove")
                privacyMigrationMessage =
                    if (remaining == 0) {
                        "MIGRASI BERHASIL. ${result.optInt("membersScanned")} profil diperiksa dan verifikasi ulang menemukan 0 item data pribadi lama tersisa."
                    } else {
                        "Migrasi dijalankan, tetapi masih ada ${remaining} item yang perlu diperiksa. Jangan bagikan APK dahulu."
                    }
                privacyMigrationFields = remaining
                showPrivacyMigrationConfirm = false
            } catch (e: Exception) {
                privacyMigrationMessage = e.message ?: "Migrasi data pribadi gagal."
            } finally {
                privacyMigrationLoading = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onBack) {
                Text("← KEMBALI")
            }

            TextButton(
                enabled = !loading && !processing,
                onClick = {
                    scope.launch { loadRequests() }
                }
            ) {
                Text("MUAT ULANG")
            }
        }

        Text(
            "PERSETUJUAN PROFIL",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )

        Text(
            "Periksa perubahan data anggota sebelum menyetujui.",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(8.dp))

        if (account.role != "super_admin") {
            Text("Halaman ini hanya dapat diakses Super Admin.")
            return@Column
        }

        OutlinedButton(
            onClick = {
                syncMemberId = ""
                syncEmail = ""
                syncMemberName = ""
                syncMessage = ""
                showAccountSyncDialog = true
            },
            enabled = !processing && !syncLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("SINKRONISASI AKUN ANGGOTA LAMA")
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("AUDIT PRIVASI DATA ANGGOTA", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Pindahkan email, alamat, data kelahiran, jenis kelamin, dan kontak darurat ke penyimpanan khusus pengelola.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    onClick = { checkPrivacyMigration() },
                    enabled = !privacyMigrationLoading && !processing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (privacyMigrationLoading) "MEMERIKSA..." else "PERIKSA DATA PRIVASI")
                }
                if (privacyMigrationMessage.isNotBlank()) {
                    Text(privacyMigrationMessage, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (message.isNotBlank()) {
            Text(
                message,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
        }

        when {
            loading -> {
                CircularProgressIndicator()
                Text("Memuat pengajuan...")
            }

            requests.isEmpty() -> {
                Text("Belum ada pengajuan yang menunggu persetujuan.")
            }

            else -> {
                Text("Jumlah pengajuan: ${requests.size}")

                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(requests) { item ->

                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement =
                                    Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    item.memberId,
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Text(
                                    "Pengaju: ${item.requestedBy}",
                                    style = MaterialTheme.typography.bodySmall
                                )

                                val newPhotoUrl =
                                    item.changes["photoUrl"].orEmpty()

                                if (newPhotoUrl.isNotBlank()) {
                                   Divider()
                                    Text(
                                        "PERBANDINGAN FOTO KTA",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement =
                                            Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment =
                                                Alignment.CenterHorizontally
                                        ) {
                                            Text("FOTO LAMA")

                                            NetworkPhotoPreview(
                                                url = item.oldPhotoUrl,
                                                label = "Foto lama belum tersedia"
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment =
                                                Alignment.CenterHorizontally
                                        ) {
                                            Text("FOTO BARU")

                                            NetworkPhotoPreview(
                                                url = newPhotoUrl,
                                                label = "Foto pengajuan tidak dapat dimuat"
                                            )
                                        }
                                    }

                                    Text(
                                        "Ketuk foto untuk memperbesar.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                Divider()

                                item.changes
                                    .filterKeys { it != "photoUrl" }
                                    .forEach { (field, value) ->
                                        Text(
                                            "$field: ${
                                                value.ifBlank {
                                                    "(kosong / hapus data)"
                                                }
                                            }",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }

                               Divider()

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement =
                                        Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        enabled = !processing,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            reviewRequest(item, true)
                                        }
                                    ) {
                                        Text("SETUJUI")
                                    }

                                    OutlinedButton(
                                        enabled = !processing,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            reviewRequest(item, false)
                                        }
                                    ) {
                                        Text("TOLAK")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAccountSyncDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!syncLoading) showAccountSyncDialog = false
            },
            title = { Text("Sinkronisasi Akun Anggota") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Gunakan untuk anggota lama yang sudah tercatat aktif tetapi belum memiliki akun login. Data anggota tidak dibuat ulang."
                    )
                    OutlinedTextField(
                        value = syncMemberId,
                        onValueChange = {
                            syncMemberId = it.uppercase().filter { ch ->
                                ch.isLetterOrDigit() || ch == '-'
                            }.take(7)
                            syncEmail = ""
                            syncMemberName = ""
                            syncMessage = ""
                        },
                        label = { Text("ID Anggota") },
                        placeholder = { Text("Contoh: PSJ-031") },
                        singleLine = true,
                        enabled = !syncLoading
                    )
                    if (syncMemberName.isNotBlank()) {
                        Text("Nama anggota: $syncMemberName")
                        OutlinedTextField(
                            value = syncEmail,
                            onValueChange = {
                                syncEmail = it.trim()
                                syncMessage = ""
                            },
                            label = { Text("Email anggota") },
                            placeholder = { Text("nama@email.com") },
                            singleLine = true,
                            enabled = !syncLoading,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "Pastikan email benar-benar milik anggota dan sudah diverifikasi sebelum mengirim link pengaturan password.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (syncMessage.isNotBlank()) {
                        Text(
                            syncMessage,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        enabled = !syncLoading &&
                            syncMemberId.matches(Regex("PSJ-\\d{3}")) &&
                            syncMemberName.isBlank(),
                        onClick = {
                            scope.launch {
                                syncLoading = true
                                syncMessage = ""
                                try {
                                    val snapshot = database
                                        .child("members")
                                        .child("active")
                                        .child(syncMemberId)
                                        .get()
                                        .await()
                                    if (!snapshot.exists()) {
                                        throw Exception("ID anggota tidak ditemukan pada members/active.")
                                    }
                                    val status = snapshot.child("status")
                                        .getValue(String::class.java).orEmpty()
                                    val aktif = snapshot.child("aktif")
                                        .getValue(Boolean::class.java)
                                    if (aktif == false ||
                                        (status.isNotBlank() &&
                                            !status.equals("aktif", true) &&
                                            !status.equals("active", true))
                                    ) {
                                        throw Exception("Status anggota tidak aktif.")
                                    }
                                    syncEmail = database.child("members").child("private")
                                        .child(syncMemberId).child("email").get().await()
                                        .getValue(String::class.java).orEmpty().trim()
                                    syncMemberName = snapshot.child("name")
                                        .getValue(String::class.java)
                                        ?: snapshot.child("nama")
                                            .getValue(String::class.java).orEmpty()
                                    syncMessage = if (syncEmail.isBlank()) {
                                        "Data anggota ditemukan. Masukkan email aktif milik anggota."
                                    } else {
                                        "Data anggota ditemukan. Periksa atau perbarui email sebelum sinkronisasi."
                                    }
                                } catch (e: Exception) {
                                    syncMessage = e.message ?: "Gagal membaca data anggota."
                                } finally {
                                    syncLoading = false
                                }
                            }
                        }
                    ) {
                        Text("CARI DATA")
                    }
                    Button(
                        enabled = !syncLoading &&
                            syncMemberId.matches(Regex("PSJ-\\d{3}")) &&
                            syncMemberName.isNotBlank() &&
                            syncEmail.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")),
                        onClick = {
                            scope.launch {
                                syncLoading = true
                                syncMessage = ""
                                try {
                                    val currentUser = com.google.firebase.auth.FirebaseAuth
                                        .getInstance().currentUser
                                        ?: throw Exception("Sesi Super Admin tidak ditemukan.")
                                    val idToken = currentUser.getIdToken(false).await().token
                                        ?: throw Exception("Token Super Admin tidak tersedia.")
                                    val resultText = withContext(Dispatchers.IO) {
                                        val connection = URL(
                                            "https://psj-community-api-v2.ancreative-id.workers.dev"
                                        ).openConnection() as HttpURLConnection
                                        try {
                                            connection.requestMethod = "POST"
                                            connection.connectTimeout = 20000
                                            connection.readTimeout = 60000
                                            connection.doOutput = true
                                            connection.setRequestProperty("Content-Type", "application/json")
                                            connection.setRequestProperty("Authorization", "Bearer $idToken")
                                            val body = JSONObject().apply {
                                                put("action", "approveMemberEmailChange")
                                                put("memberId", syncMemberId)
                                                put("email", syncEmail)
                                            }
                                            connection.outputStream.use {
                                                it.write(body.toString().toByteArray(Charsets.UTF_8))
                                            }
                                            val statusCode = connection.responseCode
                                            val stream = if (statusCode in 200..299) {
                                                connection.inputStream
                                            } else {
                                                connection.errorStream
                                            }
                                            val response = stream?.bufferedReader()
                                                ?.use { it.readText() }.orEmpty()
                                            if (statusCode !in 200..299) {
                                                val error = try {
                                                    JSONObject(response).optString(
                                                        "message",
                                                        "Sinkronisasi akun gagal."
                                                    )
                                                } catch (_: Exception) {
                                                    "Sinkronisasi akun gagal."
                                                }
                                                throw Exception(error)
                                            }
                                            response
                                        } finally {
                                            connection.disconnect()
                                        }
                                    }
                                    val payload = JSONObject(resultText)
                                    if (!payload.optBoolean("success", false)) {
                                        throw Exception(
                                            payload.optString("message", "Sinkronisasi akun gagal.")
                                        )
                                    }
                                    syncMessage = if (payload.optBoolean("emailSent", false)) {
                                        "BERHASIL. Akun ${syncMemberId} sudah disinkronkan. Link pengaturan password dikirim ke ${syncEmail}."
                                    } else {
                                        "Akun ${syncMemberId} berhasil disinkronkan, tetapi email password belum terkirim. Minta Super Admin memeriksa pengiriman email."
                                    }
                                } catch (e: Exception) {
                                    syncMessage = e.message ?: "Sinkronisasi akun gagal."
                                } finally {
                                    syncLoading = false
                                }
                            }
                        }
                    ) {
                        if (syncLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("SINKRONKAN")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !syncLoading,
                    onClick = { showAccountSyncDialog = false }
                ) {
                    Text("TUTUP")
                }
            }
        )
    }

    if (showPrivacyMigrationConfirm) {
        AlertDialog(
            onDismissRequest = {
                if (!privacyMigrationLoading) showPrivacyMigrationConfirm = false
            },
            title = { Text("KONFIRMASI MIGRASI PRIVASI") },
            text = {
                Text(
                    "Ditemukan ${privacyMigrationFields} item data lama pada ${privacyMigrationMembers} profil. Data akan dipindahkan ke members/private dan salinan dari profil umum akan dihapus. Lanjutkan?"
                )
            },
            confirmButton = {
                Button(
                    enabled = !privacyMigrationLoading,
                    onClick = { executePrivacyMigration() }
                ) {
                    Text(if (privacyMigrationLoading) "MEMPROSES..." else "YA, MIGRASIKAN")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !privacyMigrationLoading,
                    onClick = { showPrivacyMigrationConfirm = false }
                ) {
                    Text("BATAL")
                }
            }
        )
    }
}

@Composable
private fun NetworkPhotoPreview(
    url: String,
    label: String
) {
    var bitmap by remember(url) {
        mutableStateOf<Bitmap?>(null)
    }

    var failed by remember(url) {
        mutableStateOf(false)
    }

    var loading by remember(url) {
        mutableStateOf(true)
    }

    var showLarge by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(url) {
        bitmap = null
        failed = false
        loading = true

        try {
            bitmap = withContext(Dispatchers.IO) {
                val connection = URL(url).openConnection()
                connection.connectTimeout = 10000
                connection.readTimeout = 15000

                connection.getInputStream().use {
                    BitmapFactory.decodeStream(it)
                }
            }

            if (bitmap == null) {
                failed = true
            }
        } catch (e: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(155.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            loading -> {
                CircularProgressIndicator()
            }

            bitmap != null -> {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = "Pratinjau foto KTA",
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            showLarge = true
                        },
                    contentScale = ContentScale.Crop
                )
            }

            failed -> {
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    if (showLarge && bitmap != null) {
        Dialog(
            onDismissRequest = {
                showLarge = false
            }
        ) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = "Foto KTA diperbesar",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 480.dp),
                        contentScale = ContentScale.Fit
                    )

                    Spacer(Modifier.height(8.dp))

                    TextButton(
                        onClick = {
                            showLarge = false
                        }
                    ) {
                        Text("TUTUP")
                    }
                }
            }
        }
    }
}
